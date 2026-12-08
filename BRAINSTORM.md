# Pulse — brainstorming

Lecteur audio Android (musique locale + podcasts), moderne, simple, rapide.

## Principes UX
- 4 onglets seulement : **Accueil · Bibliothèque · Podcasts · Stats**. Le lecteur est un mini-player persistant qui s'ouvre en plein écran.
- Un geste = une action : tap pour jouer, cœur pour favori, balayage pour mettre en file.
- Reprise automatique : on relance l'appli, ça repart exactement où on s'était arrêté.
- Thème sombre/clair automatique, couleurs dynamiques (Material You), animations sobres.

## Lecture (le cœur)
- Media3/ExoPlayer dans un service de premier plan : la lecture continue écran éteint.
- **Notification média + écran de verrouillage** : play/pause, précédent/suivant, barre de progression, pochette. Casque Bluetooth et boutons physiques gérés.
- Vitesse (0,5x–3x), minuterie de sommeil (15/30/45/60 min ou fin du titre), aléatoire, répétition (rien/tout/un).
- Podcasts : saut -10 s / +30 s, reprise de position par épisode, marquage « écouté », vitesse mémorisée.
- Gestion du focus audio (pause sur appel, baisse du volume sur notification), pause si casque débranché.

## Bibliothèque / favoris / historique
- Scan MediaStore (MP3, M4A, FLAC, OGG...), tri par titre/artiste/album/ajout récent/durée, recherche instantanée.
- Vues : Titres, Albums, Artistes, Dossiers.
- **Favoris** (cœur) + vue dédiée ; **« Pas aimé »** (pouce bas) : exclu des lectures aléatoires/mix.
- Playlists personnelles, file d'attente modifiable.
- **Historique** d'écoute daté (reprendre, effacer), « Récemment écoutés ».
- Dernière position mémorisée pour tout contenu long (>10 min).

## Podcasts
- Recherche de podcasts (annuaire iTunes) + ajout par URL de flux RSS.
- Abonnements, derniers épisodes, progression par épisode, épisodes non écoutés mis en avant.
- Téléchargement hors ligne d'épisodes.

## Analyses sympas (onglet Stats)
- Temps d'écoute total, aujourd'hui / 7 jours / 30 jours, série de jours consécutifs (streak).
- Graphique des 7 derniers jours, répartition par heure (« tu écoutes surtout le soir »).
- Top titres, top artistes, ratio musique vs podcasts.
- Découverte : « jamais écoutés », « oubliés depuis longtemps », mix automatique « Favoris du moment ».

## Optimisation
- Tout en local (Room/SQLite), listes paresseuses (LazyColumn), pochettes chargées/cachées à la demande.
- Cache réseau podcasts, flux parsés en streaming, pas de bibliothèque tierce lourde.
- APK release minifié (R8 + shrink resources).
- Sauvegarde position toutes les quelques secondes, écriture groupée.

## Hors périmètre v1 (idées suivantes)
Égaliseur, paroles, Android Auto, widget, import/export de playlists, synchro cloud, chapitres de podcast.

## Choix techniques
Kotlin, Jetpack Compose (Material 3), Media3 (ExoPlayer + MediaSessionService), Room, DataStore, OkHttp, Coil. Min SDK 26, target 35. 100 % hors-ligne pour la musique ; Internet uniquement pour les podcasts.

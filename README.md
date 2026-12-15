# StandByMe

Une application Android qui transforme ton téléphone posé à l'horizontale en écran de veille,
dans l'esprit du mode StandBy de l'iPhone.

> **Version 2.0 : nouveaux designs.** Les écrans viennent de la maquette HTML
> « horloge écran de veille » (design v2.1) et remplacent les anciens (horloge 1.x et lecteur de musique).
> Les données météo, bourse et actus sont **des données de démonstration** : rien n'est encore relié à internet.

## Télécharger

L'APK de la version précédente (1.7) est dans [`release/StandByMe-1.7.apk`](release/StandByMe-1.7.apk).
L'APK 2.0 n'est pas encore construit.

## Fonctionnalités

- **8 cadrans** qu'on fait défiler en glissant : Classique (aiguilles), Grotesk, Serif, Arrondi, Flip,
  Météo, Soleil et Widgets. Chacun a 4 palettes de couleurs.
- **Cadran Widgets** : une pile qu'on fait défiler vers le haut ou le bas : Météo, Chrono (avec tours),
  Minuteur (sonnerie et vibration), Infos, Bourse, Actus. Un appui sur une valeur de la Bourse ouvre son graphique en grand
  (24 h, 7 jours, 1 mois).
- **Appui long** sur l'horloge : mode modification (cartes réduites), bouton **Personnaliser** pour changer les couleurs,
  engrenage pour les **Réglages** : cadrans affichés et leur ordre, widgets de la pile, nom des cadrans, animations,
  trotteuse fluide, nom du lieu météo.
- Bouton retour : ferme la fiche Bourse, les réglages puis le mode modification.
- Écran toujours allumé, plein écran. Les réglages sont gardés (SharedPreferences "standbyme_horloge").

## Structure

```
app/src/main/java/com/standbyme/app/
├── MainActivity.kt                  Plein écran, écran allumé, heure, bouton retour
├── horloge/                         Les nouveaux écrans (Compose, sans dépendance Android)
│   ├── Racine.kt                    Carrousel, gestes, mode modification, points, toast
│   ├── Cadran*.kt, Odometre.kt      Les 8 cadrans
│   ├── CadranWidgets.kt             La pile de widgets
│   ├── FicheBourse.kt               Graphique Bourse en grand
│   ├── Panneaux.kt                  Panneau des couleurs et fenêtre des réglages
│   ├── Donnees.kt                   Données de démonstration (météo, bourse, actus)
│   └── Modele.kt, Etat.kt, Env.kt, Polices.kt, Ui.kt, Icones*.kt, Emplacements.kt
├── plateforme/                      Sauvegarde des réglages, sonnerie et vibration du minuteur
└── media/                           Suivi de la musique en cours (gardé pour plus tard, plus affiché)
```

## Compiler

Prérequis : JDK 17+ et le SDK Android (plateforme 35). Crée `local.properties` :

```
sdk.dir=/chemin/vers/Android/sdk
```

Puis :

```bash
./gradlew :app:assembleDebug
```

L'APK se trouve dans `app/build/outputs/apk/debug/`.

### Version release signée

Crée à la racine un fichier `keystore.properties` (**ignoré par git**, ne le commite jamais) :

```
storeFile=/chemin/vers/ma-cle.jks
storePassword=...
keyAlias=...
keyPassword=...
```

```bash
./gradlew :app:assembleRelease
```

Sans la clé d'origine, Android refusera d'installer la nouvelle version par-dessus l'ancienne :
il faudra désinstaller l'ancienne version d'abord.

## Licences des polices

Antonio (`stby_grotesk`) et Bodoni Moda (`stby_serif`) sont distribuées sous licence SIL Open Font License 1.1.

# Pulse

Appli Android personnelle qui lit les données de ma Garmin Vivoactive 5 via la
[Garmin Connect Personal API](https://developer.garmin.com/gc-developer-program/personal/personal-faq/)
et les compare à **ma propre ligne de base** (médiane et MAD sur 28 nuits).

Pulse signale des écarts statistiques, jamais des diagnostics. Ce n'est pas un dispositif médical.

## Ce que fait la v0.1

- **Aujourd'hui** : score de récupération (0–100, une nuit dans ta moyenne vaut 70), cartes des indicateurs de la nuit
  avec l'écart à la base et un statut (Habituel / À surveiller / Inhabituel), bandeau de signal, activité du jour,
  rapport du soir après 20 h, fraîcheur des données.
- **Détail d'un indicateur** : courbe sur 7, 30 ou 90 jours avec la plage habituelle (médiane ± 1,5 dispersion robuste).
- **Signaux** : au moins 2 indicateurs physiologiques hors plage pendant 2 nuits (ou 1 indicateur inhabituel 3 nuits),
  avec historique, raisons chiffrées et contexte du journal.
- **Tendances** : pas de la semaine, minutes d'intensité (objectif OMS 150 min), dette de sommeil contre un besoin fixe.
- **Journal** : alcool, café tardif, sport, « patraque », médicament, note libre, en un tap.
- **Réglages** : clé Personal API (chiffrée avec Tink + Android Keystore), notifications matin/soir/signaux,
  sensibilité, besoin de sommeil, thème.
- **Synchro économe** : voir ci-dessous.

## Requêtes Garmin

Garmin ne publie pas de quota pour la Personal API (des 429 sont observés vers une cinquantaine de requêtes par jour).
Pulse reste sous **40 requêtes par jour**, jeton compris :

- endpoints par plage (sommeil, résumés quotidiens, VFC, Body Battery) : un appel couvre jusqu'à 28 jours ;
- une journée récupérée après midi le lendemain est stable et n'est plus jamais redemandée ;
- priorités : sommeil et résumé du jour d'abord, VFC et Body Battery s'il reste 8 appels,
  détail des nuits incomplètes (3 max par synchro) s'il en reste 16 ;
- après un 429 : aucune relance, pause jusqu'au lendemain 1 h 30 (ou `Retry-After`), progression conservée ;
- jeton d'accès gardé 24 h, chiffré ; compteur du jour visible dans Réglages.

Le premier lancement coûte environ 9 requêtes pour 42 jours d'historique, puis 10 à 20 par jour.
Les seuils sont dans `core/data/.../FetchPlanner.kt` et `RequestBudget.kt`.

## Architecture

```
app ─ navigation, Hilt, WorkManager
feature:* ─ today, detail, signals, trends, journal, settings (Compose + ViewModel)
sync ─ PulseWorker (synchro + notifications)
core:data ─ repositories (Health, Sync, Signal, Journal)
core:database (Room) · core:datastore (réglages, clé chiffrée) · data:garmin (client Personal API, JVM pur)
core:analytics ─ base, statuts, score, signaux, textes (Kotlin pur, testé sans Android)
core:model ─ types du domaine
```

Les seuils de départ sont dans `core/analytics/.../MetricThresholds.kt` et les poids du score dans
`RecoveryScore.kt`. Ils sont à recalibrer après 4 à 6 semaines de vraies données.

## Démarrer

1. Ouvre le projet dans Android Studio (JDK 17) et lance `app` sur ton téléphone.
2. Sur Garmin Connect (web) : Réglages > Personal API Key > Créer une clé. Colle-la dans Réglages > Connexion Garmin.
3. Le premier lancement récupère 42 jours d'historique. Le score apparaît après 7 nuits, les signaux après 14.

En ligne de commande : `./gradlew test` (tests unitaires) et `./gradlew assembleDebug`.

## Spike : vérifier les champs Garmin

Les noms de champs JSON de la Personal API sont repris du format Garmin Connect connu et lus de façon tolérante.
Pour confirmer ce que ta montre renvoie vraiment :

```bash
python3 -m venv .venv && source .venv/bin/activate
python -m pip install garmin-connect-personal-api-python
export GARMIN_PERSONAL_API_KEY='ta-clé'
python tools/spike/capture.py --days 7
```

Le script enregistre les réponses dans `tools/spike/data/` (ignoré par git) et liste les champs présents ou absents.
Si un champ manque ou porte un autre nom, ajuste `GarminMapper.kt` et incrémente `GarminMapper.VERSION` :
les réponses déjà stockées seront re-converties au prochain lancement.

## Versions et mises à jour

Pour publier une version : augmenter `versionName` (et `versionCode`) dans `app/build.gradle.kts`, puis merger sur `main`.
Le workflow `release.yml` crée alors le tag `v<version>` et la release GitHub avec l'APK. Un merge sans changement de version ne publie rien.

Les releases sont signées avec **une clé stable**, fournie par quatre secrets GitHub (`PULSE_KEYSTORE_BASE64`,
`PULSE_KEYSTORE_PASSWORD`, `PULSE_KEY_ALIAS`, `PULSE_KEY_PASSWORD`). Sans eux, le workflow refuse de publier :
un APK signé avec une autre clé ne pourrait pas mettre à jour l'appli installée.

L'appli vérifie la dernière release (au plus une fois par jour en arrière-plan, et à l'ouverture), notifie une nouvelle
version et l'installe depuis Réglages > Mises à jour. Les données sont conservées : même identifiant, même clé,
migrations Room explicites (jamais de migration destructive).

Les APK de test des PR s'installent à côté, sous le nom « Pulse (test) » (`io.github.marshalljr.pulse.debug`),
sans jamais toucher à l'appli principale.

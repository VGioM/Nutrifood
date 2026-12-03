# Nutrifood

Manger mieux et savoir cuisiner, sur Android : des milliers de recettes du monde entier, un scanner de produits, un journal alimentaire et une liste de courses. Sans compte, sans publicité, sans pistage.

<p>
<img src="docs/screenshots/recettes.png" width="200" alt="Recettes par ingrédients">
<img src="docs/screenshots/recette.png" width="200" alt="Une recette">
<img src="docs/screenshots/produit.png" width="200" alt="Fiche produit">
<img src="docs/screenshots/journal.png" width="200" alt="Journal">
</p>

| | |
|---|---|
| 🍲 **Recettes** | Près de 7 000 recettes de 103 cuisines du monde (Wikilivres en français, et les livres de cuisine Wikibooks anglais, espagnol, italien et allemand traduits), dont 2 500 avec photo, hors connexion. Recherche par nom ou **avec tes ingrédients** : celles qui les ont tous d'abord, puis celles qui en ont une partie (« avec banane · sans chantilly »). L'accueil propose d'abord ton objectif et des idées pour aujourd'hui, puis les catégories à parcourir : type de plat, cuisines du monde, végétarien, favoris. |
| 👩‍🍳 **Cuisiner** | Quantités recalculées selon le nombre de personnes, ingrédients à cocher, mode cuisine pas à pas en grand (écran toujours allumé) avec minuteurs détectés dans le texte (« cuire 10 minutes »). |
| 🎯 **Profil et objectifs** | Objectif (perdre du poids, garder son poids, prendre du muscle), sexe, âge, taille, poids, activité : calories et protéines/glucides/lipides du jour calculés automatiquement (formule de Mifflin-St Jeor), modifiables. Poids et taille importables depuis Santé Connect. |
| ⚠️ **Allergies et régime** | Les 14 allergènes européens, végétarien, végétalien : alerte sur les produits scannés (allergènes et traces), recettes concernées cachées ou signalées. |
| 💡 **Conseils** | Ce qu'il reste à manger aujourd'hui, bilan des 7 derniers jours, idées de recettes qui comblent ce qui manque, aliments à privilégier pour ton objectif, conseils sur chaque produit scanné. |
| 📷 **Scanner** | Code-barres lu sur le téléphone (sans Google) ; fiche Open Food Facts : Nutri-Score, NOVA, Green-Score, huile de palme, végétarien/végétalien, repères pour 100 g, allergènes et traces, additifs, ingrédients, et produits similaires **mieux notés**. Lampe pour les rayons sombres. |
| 📒 **Journal** | Repas du jour et calories, protéines, glucides, lipides par rapport à tes objectifs, les 7 derniers jours. Ajout depuis plus de 2 000 aliments (table Ciqual de l'ANSES), un produit scanné, une recette (« J'en ai mangé ») ou **une photo du repas** : Nutrifood propose les plats qui ressemblent le plus (analyse sur le téléphone), tu choisis et ajustes la portion. Touche une ligne pour la modifier (nom, quantité, repas). |
| 📊 **Statistiques** | Par jour, semaine, mois ou année, avec un récapitulatif en quelques phrases : calories (jour par jour, ou mois par mois), protéines/glucides/lipides, fibres, sucres, sel, fruits et légumes par rapport aux repères, régularité, repas, aliments les plus fréquents et les plus caloriques, nouveaux aliments, recettes et cuisines découvertes, Nutri-Score des produits mangés, évolution du poids, et comparatif avec la période d'avant. Un calendrier pour aller directement à n'importe quelle date (statistiques et journal). |
| 💾 **Sauvegarde** | Tout (journal depuis le début, courses, placard, semaine, produits, pesées, recettes, favoris, profil) dans un fichier `.json` : à la main, ou chaque jour automatiquement dans le dossier de ton choix (les 14 dernières sont gardées). Restauration avec aperçu du contenu. |
| 🧮 **Nutrition des recettes** | Estimation par personne à partir des ingrédients (affichée seulement quand assez d'ingrédients sont reconnus). |
| 🛒 **Courses** | Depuis une recette (seulement ce qui manque), depuis ta semaine, ou à la main ; à cocher, à partager. |
| 🗓️ **Ma semaine** | Repas prévus jour par jour, et la liste de courses de toute la semaine en un geste. |
| 🥫 **Mon placard** | Ce que tu as chez toi : « Que cuisiner avec mon placard ? ». |
| ✍️ **Mes recettes** | Écrire les tiennes, importer depuis un lien (Marmiton, 750g, CuisineAZ, blogs : « Partager » depuis le navigateur suffit), importer ou exporter un fichier. |

## Installer

Télécharge l'APK de la [dernière version](https://github.com/VGioM/Nutrifood/releases/latest), ou passe par [Dépôt](https://github.com/VGioM/Depot). Sur GrapheneOS, laisse l'autorisation « Réseau » activée (fiches produits, photos des recettes, mises à jour).

## Tes livres de cuisine

Les recettes de tes propres livres (PDF) peuvent être converties en un fichier `.json` à importer dans **Plus › Mes recettes › Importer un fichier**. Ce fichier reste sur ton téléphone : il n'est jamais publié ici (droits d'auteur). Format :

```json
{"recettes": [
  {"t": "Quiche lorraine", "n": 6, "k": ["Plat"], "o": ["française", "lorraine"],
   "i": [{"h": "Pâte"}, {"x": "250 g de farine"}, {"x": "125 g de beurre"}],
   "s": ["Préchauffer le four à 180 °C.", {"h": "Garniture"}, "Battre les œufs et la crème."],
   "src": "Mon livre, p. 42"}
]}
```

`t` nom, `n` personnes, `k` type, `o` cuisine, `i` ingrédients (`h` = sous-titre), `s` étapes, `d` description, `min` durée en minutes.

## Sources et licences

- Recettes : [Wikilivres « Livre de cuisine »](https://fr.wikibooks.org/wiki/Livre_de_cuisine) et les livres de cuisine Wikibooks en anglais, espagnol, italien et allemand (traduits automatiquement avec OPUS-MT) ; photos des plats : Wikimedia Commons, licence CC BY-SA 4.0 ; chaque recette renvoie à sa page d'origine.
- Valeurs nutritionnelles : [table Ciqual 2020](https://ciqual.anses.fr) de l'ANSES (licence ouverte Etalab).
- Produits : [Open Food Facts](https://world.openfoodfacts.org) (ODbL).
- Reconnaissance des plats : [MobileCLIP](https://github.com/apple/ml-mobileclip) d'Apple (voir `licenses/`).
- Codes-barres : [ZXing](https://github.com/zxing/zxing) (Apache 2.0).

Les objectifs et estimations sont des repères, pas un avis médical.

## Compiler

JDK 21, puis `./gradlew assembleDebug`. Publication : `scripts/release.sh x.y.z "notes"` (APK signé localement).

## Licence

GPL 3.0 (code) ; données : voir ci-dessus.

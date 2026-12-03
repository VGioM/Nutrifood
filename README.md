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
| 🍲 **Recettes** | Plus de 4 600 recettes de 97 cuisines du monde (Wikilivres, et le Cookbook anglais traduit), hors connexion. Recherche par nom ou **avec tes ingrédients** : celles qui les ont tous d'abord, puis celles qui en ont une partie (« avec banane · sans chantilly »). Filtres : type de plat, cuisine du monde, végétarien, favoris. |
| 👩‍🍳 **Cuisiner** | Quantités recalculées selon le nombre de personnes, ingrédients à cocher, mode cuisine pas à pas en grand (écran toujours allumé) avec minuteurs détectés dans le texte (« cuire 10 minutes »). |
| 📷 **Scanner** | Code-barres lu sur le téléphone (sans Google) ; fiche Open Food Facts : Nutri-Score, NOVA, repères pour 100 g, allergènes, additifs, ingrédients, et produits similaires **mieux notés**. |
| 📒 **Journal** | Repas du jour et calories, protéines, glucides, lipides par rapport à tes objectifs, les 7 derniers jours. Ajout depuis plus de 2 000 aliments (table Ciqual de l'ANSES), un produit scanné, une recette (« J'en ai mangé ») ou **une photo du repas** : Nutrifood propose les plats qui ressemblent le plus (analyse sur le téléphone), tu choisis et ajustes la portion. |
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

- Recettes : [Wikilivres « Livre de cuisine »](https://fr.wikibooks.org/wiki/Livre_de_cuisine) et [Wikibooks « Cookbook »](https://en.wikibooks.org/wiki/Cookbook:Table_of_Contents) (traduit automatiquement avec OPUS-MT), licence CC BY-SA 4.0 ; chaque recette renvoie à sa page d'origine.
- Valeurs nutritionnelles : [table Ciqual 2020](https://ciqual.anses.fr) de l'ANSES (licence ouverte Etalab).
- Produits : [Open Food Facts](https://world.openfoodfacts.org) (ODbL).
- Reconnaissance des plats : [MobileCLIP](https://github.com/apple/ml-mobileclip) d'Apple (voir `licenses/`).
- Codes-barres : [ZXing](https://github.com/zxing/zxing) (Apache 2.0).

Les objectifs et estimations sont des repères, pas un avis médical.

## Compiler

JDK 21, puis `./gradlew assembleDebug`. Publication : `scripts/release.sh x.y.z "notes"` (APK signé localement).

## Licence

GPL 3.0 (code) ; données : voir ci-dessus.

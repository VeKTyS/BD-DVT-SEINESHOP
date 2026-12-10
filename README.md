# Seine & Shop 360

Projet Big Data EFREI (ING3, LSI)
## Prérequis

- Docker Desktop démarré. C'est tout : Java, Maven et Spark tournent dans des conteneurs.
- Le contenu du zip `data-sources_seine_shop.zip` décompressé dans `data/`
  (le dossier doit contenir `catalogue_produits.csv`, `clients_crm.csv`, `magasins.json`,
  `commandes_web/` et `ventes_magasins/`). Il n'est pas versionné.

## Lancer
```bash
# 1. Démarrer MongoDB (reste en fond, accessible sur 127.0.0.1:27017)
docker compose up -d --wait

# 2. Compiler, lancer les tests, construire le jar
docker compose run --rm maven mvn -B package

# 3. Lancer un job
docker compose run --rm spark /opt/spark/bin/spark-submit \
  --master "local[*]" --class fr.seineshop.jobs.SmokeTest target/seineshop-0.1.0.jar

# Étape 1 : lire les 5 sources et les recopier en Parquet dans output/raw/
docker compose run --rm spark /opt/spark/bin/spark-submit \
  --master "local[*]" --driver-memory 4g \
  --class fr.seineshop.jobs.Ingestion target/seineshop-0.1.0.jar

# Arrêter MongoDB (les données restent dans le volume Docker)
docker compose down
```

Le premier lancement télécharge les images et les dépendances (plusieurs minutes) ;
les suivants réutilisent le cache.

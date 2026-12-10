# Seine & Shop — datasources du projet Big Data

Ces datasources contiennent les données sources internes de l'enseigne Seine & Shop.

Les données sont des **extractions brutes des systèmes de l'enseigne** : elles n'ont subi aucun contrôle
de qualité. Le profilage et le nettoyage font partie du travail demandé.

```
Seine & Shop 360/
├── data-sources_seine_shop/
│   ├── ventes_magasins/AAAA-MM/Mxxx_AAAA-MM.csv   S1  tickets de caisse (1 fichier par magasin et par mois)
│   ├── commandes_web/commandes_AAAA-MM.jsonl      S2  commandes web et application (JSON Lines)
│   ├── catalogue_produits.csv                     S3  catalogue produits
│   ├── clients_crm.csv                            S4  export du CRM
│   └── magasins.json                              S5  référentiel des magasins
├── generateur_kafka/                              S6 et S7 : générateur de flux (pour la partie 2, non fourni)

```

## 1. Données sources

| Source | Volume | Description |
|---|---|---|
| S1 ventes magasins | ≈ 876 000 lignes, 4 185 fichiers | Une ligne par article d'un ticket : `ticket_id`, `code_magasin`, `date_heure`, `sku`, `quantite`, `prix_unitaire`, `remise`, `carte_fidelite`, `mode_paiement`. Les fichiers proviennent des systèmes de caisse de chaque magasin, qui ne sont pas tous configurés de la même façon. |
| S2 commandes web | ≈ 125 000 commandes, 37 fichiers | Une commande JSON par ligne, avec le client, l'adresse de livraison et un tableau de lignes. La plateforme e-commerce a été mise à jour pendant l'été 2024. |
| S3 catalogue | ≈ 3 200 lignes | Référentiel produits issu de l'outil achats (séparateur `;`). |
| S4 CRM | ≈ 53 000 lignes | Fiches clients issues de plusieurs campagnes de saisie (magasin, web, jeux-concours). |
| S5 magasins | 120 magasins | Tableau JSON : adresse, code commune INSEE, coordonnées, surface, dates d'ouverture et de fermeture. |

Remarques utiles :

- les dates et heures des caisses sont en heure locale (Europe/Paris), celles de la plateforme web en UTC ;
- les montants sont exprimés en euros TTC ; `remise` est un taux (0,30 = 30 %) ;
- un ticket dont l'identifiant commence par `R` est un ticket de retour ;
- `sku` désigne le même produit dans toutes les sources, mais pas forcément sous la même forme.
- d'autres sont indiquées dans le sujet du projet.


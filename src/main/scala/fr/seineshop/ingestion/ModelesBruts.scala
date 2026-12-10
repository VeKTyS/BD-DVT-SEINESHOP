package fr.seineshop.ingestion

/*
 * Une case class par source, champ pour champ comme dans les fichiers.
 * Elle sert deux fois : de schéma pour spark.read, et de type pour .as[...].
 *
 * Tout est en String, volontairement : si on déclarait prix_unitaire en Double,
 * Spark remplacerait "16,99 €" par null sans prévenir, et le défaut disparaîtrait
 * avant même d'avoir été mesuré. Le typage se fait au nettoyage (étape 3).
 */

/** S1 — une ligne de ticket de caisse. */
final case class VenteBrute(
  ticket_id: String,
  code_magasin: String,
  date_heure: String,
  sku: String,
  quantite: String,
  prix_unitaire: String,
  remise: String,
  carte_fidelite: String,
  mode_paiement: String
)

/** S3 — un produit du catalogue. */
final case class ProduitBrut(
  sku: String,
  libelle: String,
  marque: String,
  categorie: String,
  sous_categorie: String,
  prix_achat_ht: String,
  prix_vente_ttc: String,
  date_creation: String,
  date_maj: String,
  actif: String
)

/** S4 — une fiche client du CRM. */
final case class ClientBrut(
  id_client: String,
  civilite: String,
  nom: String,
  prenom: String,
  email: String,
  telephone: String,
  date_naissance: String,
  adresse: String,
  code_postal: String,
  ville: String,
  carte_fidelite: String,
  optin_email: String,
  date_inscription: String,
  id_web: String
)

/** S5 — un magasin du référentiel. */
final case class AdresseMagasinBrute(rue: String, code_postal: String, ville: String)
final case class CoordonneesBrutes(lat: String, lon: String)
final case class MagasinBrut(
  code_magasin: String,
  nom: String,
  adresse: AdresseMagasinBrute,
  code_commune: String,
  coordonnees: CoordonneesBrutes,
  surface_m2: String,
  format: String,
  date_ouverture: String,
  date_fermeture: String
)

/**
 * S2 — une commande web. La plateforme a changé à l'été 2024 :
 *  - avant : date dans created_at (epoch ms), adresse dans shipping (postal_code) ;
 *  - après : date dans order_ts (ISO 8601), adresse dans delivery (zip), promo_code en plus.
 * Le schéma contient l'union des deux versions : chaque ligne remplit l'une, l'autre reste null.
 * _corrupt_record reçoit le texte des lignes qui ne sont pas du JSON valide (lignes coupées).
 */
final case class ClientWebBrut(web_user_id: String, email: String, first_name: String, last_name: String)
final case class LivraisonAvant2024(street: String, postal_code: String, city: String)
final case class LivraisonApres2024(street: String, zip: String, city: String)
final case class LigneCommandeBrute(sku: String, category: String, qty: String, unit_price: String, discount_rate: String)
final case class CommandeBrute(
  order_id: String,
  created_at: String,
  order_ts: String,
  channel: String,
  customer: ClientWebBrut,
  shipping: LivraisonAvant2024,
  delivery: LivraisonApres2024,
  lines: Seq[LigneCommandeBrute],
  shipping_fee: String,
  payment: String,
  status: String,
  promo_code: String,
  _corrupt_record: String
)

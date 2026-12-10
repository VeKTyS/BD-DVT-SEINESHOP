package fr.seineshop.ingestion

import fr.seineshop.SessionSparkTest
import org.scalatest.funsuite.AnyFunSuite

import java.nio.charset.StandardCharsets.ISO_8859_1
import java.nio.file.Files

/**
 * Tests d'intégration des lecteurs : chaque test reproduit, en miniature,
 * un défaut réellement observé dans les fichiers fournis.
 */
class LecteursSpec extends AnyFunSuite with SessionSparkTest {

  // ---------- S1 ventes ----------

  test("ventes : les fichiers en ';' et en ',' sont lus ensemble, valeurs brutes intactes") {
    val dir = dossierTemp()
    ecrire(dir, "2023-01/M003_2023-01.csv",
      """ticket_id;code_magasin;date_heure;sku;quantite;prix_unitaire;remise;carte_fidelite;mode_paiement
        |TM0031;M003;02/01/2023 18:17;00001990;1;47,99;0;N/A;Carte bancaire
        |""".stripMargin)
    ecrire(dir, "2023-07/M102_2023-07.csv",
      """ticket_id,code_magasin,date_heure,sku,quantite,prix_unitaire,remise,carte_fidelite,mode_paiement
        |TM1021,M102,2023-07-01 09:28:00,1208,1,90.99,,N/A,Carte bancaire
        |""".stripMargin)
    ecrire(dir, ".DS_Store", "fichier parasite à ignorer")

    val ventes = Lecteurs.ventes(spark, dir.toString).collect().sortBy(_.ticket_id)

    assert(ventes.map(_.ticket_id).toSeq == Seq("TM0031", "TM1021"))
    // Chaque format est conservé tel quel : le nettoyage s'en chargera.
    assert(ventes.map(_.prix_unitaire).toSeq == Seq("47,99", "90.99"))
    assert(ventes.map(_.date_heure).toSeq == Seq("02/01/2023 18:17", "2023-07-01 09:28:00"))
    assert(ventes.map(_.sku).toSeq == Seq("00001990", "1208"))
    assert(ventes(1).remise == null) // champ vide -> null
  }

  test("ventes : un fichier de caisse en Latin-1 garde ses accents") {
    val dir = dossierTemp()
    val contenu =
      """ticket_id;code_magasin;date_heure;sku;quantite;prix_unitaire;remise;carte_fidelite;mode_paiement
        |TM0101;M010;02/01/2023 18:17;00001990;1;85,99;0;N/A;Espèces
        |""".stripMargin
    Files.write(dir.resolve("M010_2023-01.csv"), contenu.getBytes(ISO_8859_1))
    ecrire(dir, "M003_2023-01.csv", contenu.replace("TM0101;M010", "TM0031;M003")) // même contenu, en UTF-8

    val ventes = Lecteurs.ventes(spark, dir.toString).collect()

    assert(ventes.length == 2)
    assert(ventes.forall(_.mode_paiement == "Espèces"))
  }

  test("ventes : une ligne tronquée est gardée, ses champs manquants valent null") {
    val dir = dossierTemp()
    ecrire(dir, "M061.csv",
      """ticket_id;code_magasin;date_heure;sku;quantite;prix_unitaire;remise;carte_fidelite;mode_paiement
        |TM0611;M061;19/01/2023 17:32;00001738;1
        |""".stripMargin)

    val v = Lecteurs.ventes(spark, dir.toString).collect().head

    assert(v.quantite == "1")
    assert(v.prix_unitaire == null && v.mode_paiement == null)
  }

  // ---------- S2 commandes web ----------

  private val commandeAvant2024 =
    """{"order_id": "WEB-1", "created_at": 1672530659000, "channel": "web", "customer": {"web_user_id": "W1", "email": "a@b.fr", "first_name": "A", "last_name": "B"}, "shipping": {"street": "1 rue X", "postal_code": 13080, "city": "Aix"}, "lines": [{"sku": "00001574", "category": "TECH_AUDIO", "qty": 1, "unit_price": 63.99, "discount_rate": 0.0}], "shipping_fee": 4.99, "payment": "CB", "status": "delivered"}"""
  private val commandeApres2024 =
    """{"order_id": "WEB-2", "order_ts": "2025-12-01T18:44:28Z", "channel": "APP", "customer": {"web_user_id": null, "email": "c@d.fr", "first_name": "C", "last_name": "D"}, "delivery": {"street": "2 rue Y", "zip": "34120", "city": "Lézignan"}, "lines": [{"sku": "00002219", "category": "TECH_TV", "qty": 1, "unit_price": "426,99", "discount_rate": 0.3}], "shipping_fee": 0.0, "payment": "CB", "status": "delivered", "promo_code": null}"""
  private val commandeCoupee =
    """{"order_id": "WEB-3", "created_at": 1673205257000, "channel": "web", "shipping": {"street": "184 ave"""

  test("commandes : ancien et nouveau schéma cohabitent, les nombres sont lus en texte") {
    val dir = dossierTemp()
    ecrire(dir, "commandes.jsonl", Seq(commandeAvant2024, commandeApres2024).mkString("\n"))

    val cmd = Lecteurs.commandes(spark, dir.toString).collect().sortBy(_.order_id)
    val (avant, apres) = (cmd(0), cmd(1))

    assert(avant.created_at == "1672530659000" && avant.order_ts == null)
    assert(avant.shipping.postal_code == "13080" && avant.delivery == null)
    assert(apres.order_ts == "2025-12-01T18:44:28Z" && apres.created_at == null)
    assert(apres.delivery.zip == "34120" && apres.shipping == null)
    // unit_price est un nombre dans l'une, une chaîne dans l'autre : les deux arrivent en texte.
    assert(avant.lines.head.unit_price == "63.99")
    assert(apres.lines.head.unit_price == "426,99")
    assert(cmd.forall(_._corrupt_record == null))
  }

  test("commandes : une ligne JSON coupée est conservée dans _corrupt_record") {
    val dir = dossierTemp()
    ecrire(dir, "commandes.jsonl", Seq(commandeAvant2024, commandeCoupee).mkString("\n"))

    val cmd = Lecteurs.commandes(spark, dir.toString).collect()
    val corrompues = cmd.filter(_._corrupt_record != null)

    assert(cmd.length == 2)
    assert(corrompues.length == 1)
    assert(corrompues.head._corrupt_record == commandeCoupee)
  }

  // ---------- S3 catalogue ----------

  test("catalogue : séparateur ';', prix avec virgule et symbole € gardés en texte") {
    val dir = dossierTemp()
    val f = ecrire(dir, "catalogue.csv",
      """sku;libelle;marque;categorie;sous_categorie;prix_achat_ht;prix_vente_ttc;date_creation;date_maj;actif
        |1;Poêle Urban 177;Atelier Lutèce;Maison;Cuisine;8,10;15,99;2019-02-28;2020-02-15;O
        |SKU-000003;Bouilloire Max 264;Atelier Lutèce;Maison;Cuisine;6,53;16,99 €;2017-12-03;2018-07-06;true
        |""".stripMargin)

    val p = Lecteurs.catalogue(spark, f.toString).collect().sortBy(_.sku)

    assert(p.map(_.prix_vente_ttc).toSeq == Seq("15,99", "16,99 €"))
    assert(p.head.libelle == "Poêle Urban 177") // accents préservés
  }

  // ---------- S4 clients ----------

  test("clients : le BOM en tête de fichier ne décale pas la première colonne") {
    val dir = dossierTemp()
    val f = ecrire(dir, "clients.csv",
      "﻿" +
        """"id_client","civilite","nom","prenom","email","telephone","date_naissance","adresse","code_postal","ville","carte_fidelite","optin_email","date_inscription","id_web"
          |"C0049465","M.","Brunet","Raphaël","r@sfr.fr","06.25.94.91.15","1900-01-01","90 rue de la Paix","94000","CRÉTEIL","427059393","oui","2025-11-15","W57584116"
          |""".stripMargin)

    val c = Lecteurs.clients(spark, f.toString).collect().head

    assert(c.id_client == "C0049465")
    assert(c.ville == "CRÉTEIL" && c.id_web == "W57584116")
  }

  // ---------- S5 magasins ----------

  private val magasinsJson =
    """[
      |  {
      |    "code_magasin": "M001",
      |    "nom": "Seine & Shop Paris 1er",
      |    "adresse": {"rue": "61 avenue Jean Jaurès", "code_postal": "75001", "ville": "PARIS"},
      |    "code_commune": "75101",
      |    "coordonnees": {
      |      "lat": xxxxxx,
      |      "lon": xxxxxxx
      |    },
      |    "surface_m2": 1100,
      |    "format": "standard",
      |    "date_ouverture": "14/05/2009",
      |    "date_fermeture": null
      |  },
      |  {
      |    "code_magasin": "M002",
      |    "nom": "Seine & Shop Paris 18e",
      |    "adresse": {"rue": "114 rue Victor Hugo", "code_postal": 75018, "ville": "Paris"},
      |    "code_commune": "75118",
      |    "coordonnees": null,
      |    "surface_m2": "1780",
      |    "format": "standard",
      |    "date_ouverture": "2001-07-15",
      |    "date_fermeture": null
      |  }
      |]
      |""".stripMargin

  test("magasins : sans réparation, Spark ne sait pas lire le fichier livré") {
    // Ce test documente pourquoi Lecteurs.magasins ne fait pas un simple spark.read.json.
    val f = ecrire(dossierTemp(), "magasins.json", magasinsJson)
    val naif = spark.read.option("multiLine", "true").json(f.toString)
    assert(naif.columns.toSeq == Seq("_corrupt_record"))
  }

  test("magasins : le fichier est lu, xxxxxx est gardé en texte, les autres valeurs sont intactes") {
    val f = ecrire(dossierTemp(), "magasins.json", magasinsJson)

    val m = Lecteurs.magasins(spark, f.toString).collect().sortBy(_.code_magasin)

    assert(m.map(_.code_magasin).toSeq == Seq("M001", "M002"))
    assert(m(0).coordonnees.lat == "xxxxxx" && m(0).coordonnees.lon == "xxxxxxx")
    assert(m(1).coordonnees == null)
    assert(m(0).surface_m2 == "1100" && m(1).surface_m2 == "1780")
    assert(m(1).adresse.code_postal == "75018") // nombre dans le fichier, texte ici
  }
}

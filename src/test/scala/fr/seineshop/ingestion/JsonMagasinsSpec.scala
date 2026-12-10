package fr.seineshop.ingestion

import org.scalatest.funsuite.AnyFunSuite

/** Test unitaire pur (sans Spark) de la réparation de magasins.json. */
class JsonMagasinsSpec extends AnyFunSuite {

  import JsonMagasins.guillemetsAuxValeursNues

  test("une valeur nue est mise entre guillemets, avec ou sans virgule après") {
    val avant =
      """    "lat": xxxxxx,
        |    "lon": xxxxxxx
        |""".stripMargin
    val apres =
      """    "lat": "xxxxxx",
        |    "lon": "xxxxxxx"
        |""".stripMargin
    assert(guillemetsAuxValeursNues(avant) == apres)
  }

  test("null, true, false, nombres et chaînes ne sont pas touchés") {
    val json =
      """    "lat": null,
        |    "ferme": false,
        |    "actif": true,
        |    "surface_m2": 1100,
        |    "lon": 2.35
        |""".stripMargin
    assert(guillemetsAuxValeursNues(json) == json)
  }

  test("un mot à l'intérieur d'une chaîne n'est pas touché") {
    val json = """    "nom": "Seine & Shop: Paris, centre","""
    assert(guillemetsAuxValeursNues(json) == json)
  }
}

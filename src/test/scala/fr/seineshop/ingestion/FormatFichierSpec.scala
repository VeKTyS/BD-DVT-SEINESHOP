package fr.seineshop.ingestion

import org.scalatest.funsuite.AnyFunSuite

import java.nio.charset.StandardCharsets.{ISO_8859_1, UTF_8}

/** Test unitaire pur (sans Spark) de la détection séparateur / encodage. */
class FormatFichierSpec extends AnyFunSuite {

  private val entetePV = "ticket_id;code_magasin;mode_paiement\n"
  private val enteteV = "ticket_id,code_magasin,mode_paiement\n"

  test("';' en UTF-8") {
    val octets = (entetePV + "T1;M003;Espèces\n").getBytes(UTF_8)
    assert(FormatFichier.de(octets) == FormatFichier(";", "UTF-8"))
  }

  test("',' en UTF-8") {
    val octets = (enteteV + "T1,M102,Espèces\n").getBytes(UTF_8)
    assert(FormatFichier.de(octets) == FormatFichier(",", "UTF-8"))
  }

  test("';' en Latin-1 : le 'è' sur un octet n'est pas de l'UTF-8 valide") {
    val octets = (entetePV + "T1;M010;Espèces\n").getBytes(ISO_8859_1)
    assert(FormatFichier.de(octets) == FormatFichier(";", "ISO-8859-1"))
  }

  test("l'accent tout à la fin du fichier est quand même détecté") {
    val debut = (entetePV + "T1;M010;Carte bancaire\n" * 10000).getBytes(UTF_8)
    val fin = "T2;M010;Espèces\n".getBytes(ISO_8859_1)
    assert(FormatFichier.de(debut ++ fin).encodage == "ISO-8859-1")
  }

  test("un fichier sans accent est vu comme UTF-8 (les deux lectures donnent le même texte)") {
    val octets = (entetePV + "T1;M010;Carte bancaire\n").getBytes(UTF_8)
    assert(FormatFichier.de(octets).encodage == "UTF-8")
  }
}

package fr.seineshop.ingestion

import org.apache.spark.sql.types.StructType
import org.apache.spark.sql.{Dataset, Encoders, SparkSession}

import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets.{ISO_8859_1, UTF_8}
import java.nio.charset.{CharacterCodingException, CodingErrorAction}
import java.nio.file.{Files, Paths}
import scala.jdk.CollectionConverters._
import scala.reflect.runtime.universe.TypeTag

/** Lecture de chaque source brute en Dataset typé, sans rien corriger. */
object Lecteurs {

  /** Schéma Spark déduit d'une case class : une seule définition pour le schéma et le type. */
  private def schemaDe[T <: Product: TypeTag]: StructType = Encoders.product[T].schema

  /**
   * S1. Les caisses n'écrivent pas toutes pareil. Trois familles de fichiers :
   *  - séparateur "," en UTF-8 ;
   *  - séparateur ";" en UTF-8 ;
   *  - séparateur ";" en Latin-1 (ISO-8859-1), qui donnerait "Espèces" lu en UTF-8.
   * Spark n'applique qu'un séparateur et un encodage par lecture : on range donc
   * chaque fichier dans sa famille, on lit chaque famille, puis on les réunit.
   * Le rangement se fait sur le driver avec java.nio : valable en local, pas sur HDFS.
   */
  def ventes(spark: SparkSession, dossier: String): Dataset[VenteBrute] = {
    import spark.implicits._
    val fichiers = fichiersCsv(dossier)
    require(fichiers.nonEmpty, s"aucun fichier CSV dans $dossier")

    fichiers
      .groupBy(f => FormatFichier.de(Files.readAllBytes(Paths.get(f))))
      .toSeq
      .sortBy(_._1.toString)
      .map { case (format, groupe) =>
        spark.read
          .schema(schemaDe[VenteBrute])
          .option("header", "true")
          .option("sep", format.separateur)
          .option("encoding", format.encodage)
          .csv(groupe: _*)
          .as[VenteBrute]
      }
      .reduce(_ union _)
  }

  /** S2. JSON : les lignes invalides vont dans _corrupt_record*/
  def commandes(spark: SparkSession, dossier: String): Dataset[CommandeBrute] = {
    import spark.implicits._
    spark.read
      .schema(schemaDe[CommandeBrute])
      .option("mode", "PERMISSIVE")
      .option("columnNameOfCorruptRecord", "_corrupt_record")
      .json(dossier)
      .as[CommandeBrute]
  }

  /** S3. CSV séparé par ";". */
  def catalogue(spark: SparkSession, chemin: String): Dataset[ProduitBrut] = {
    import spark.implicits._
    spark.read
      .schema(schemaDe[ProduitBrut])
      .option("header", "true")
      .option("sep", ";")
      .csv(chemin)
      .as[ProduitBrut]
  }

  /**
   * S4. CSV standard. Le fichier commence par un BOM (3 octets invisibles) :
   * comme on fournit le schéma, la ligne d'en-tête est sautée et le BOM avec elle.
   */
  def clients(spark: SparkSession, chemin: String): Dataset[ClientBrut] = {
    import spark.implicits._
    spark.read
      .schema(schemaDe[ClientBrut])
      .option("header", "true")
      .csv(chemin)
      .as[ClientBrut]
  }

  /**
   * S5. Le fichier livré n'est pas du JSON valide ("lat": xxxxxx, sans guillemets) :
   * Spark ne peut pas le lire tel quel. On le lit comme un seul texte, on met entre
   * guillemets les valeurs nues, puis on le donne au lecteur JSON. La valeur "xxxxxx"
   * est gardée telle quelle : c'est le nettoyage qui décidera d'en faire un null.
   */
  def magasins(spark: SparkSession, chemin: String): Dataset[MagasinBrut] = {
    import spark.implicits._
    val texte = spark.read.option("wholetext", "true").text(chemin).as[String]
    spark.read
      .schema(schemaDe[MagasinBrut])
      .json(texte.map(JsonMagasins.guillemetsAuxValeursNues))
      .as[MagasinBrut]
  }

  private def fichiersCsv(dossier: String): Seq[String] = {
    val flux = Files.walk(Paths.get(dossier))
    try flux.iterator().asScala
      .filter(p => Files.isRegularFile(p) && p.toString.endsWith(".csv"))
      .map(_.toString)
      .toVector
      .sorted
    finally flux.close()
  }

}

/** Séparateur et encodage d'un fichier CSV de caisse. */
final case class FormatFichier(separateur: String, encodage: String)

object FormatFichier {

  /**
   * Déduit le format à partir du contenu du fichier :
   *  - séparateur : ";" s'il apparaît dans la ligne d'en-tête, sinon "," ;
   *  - encodage : UTF-8 si tout le fichier se décode en UTF-8, sinon ISO-8859-1.
   * Tout le fichier est testé, car le premier accent peut être n'importe où.
   * Le décodeur est strict (REPORT) : par défaut Java remplacerait l'erreur par "è".
   */
  def de(octets: Array[Byte]): FormatFichier = {
    val entete = new String(octets.takeWhile(_ != '\n'), ISO_8859_1)
    val separateur = if (entete.contains(";")) ";" else ","
    FormatFichier(separateur, if (estUtf8(octets)) "UTF-8" else "ISO-8859-1")
  }

  private def estUtf8(octets: Array[Byte]): Boolean =
    try {
      UTF_8.newDecoder()
        .onMalformedInput(CodingErrorAction.REPORT)
        .onUnmappableCharacter(CodingErrorAction.REPORT)
        .decode(ByteBuffer.wrap(octets))
      true
    } catch { case _: CharacterCodingException => false }
}

/** Réparation minimale de magasins.json, isolée pour être testée seule. */
object JsonMagasins {

  /*
   * Une ligne de la forme   "cle": valeur_nue,   (valeur_nue = un mot sans guillemets)
   * en dehors de null / true / false, qui sont du JSON valide.
   * Ancré sur une ligne entière : on s'appuie sur le fait que le fichier a une clé
   * par ligne, ce qui évite de toucher au contenu des chaînes.
   */
  private val ValeurNue = """(?m)^([ \t]*"[^"]+"[ \t]*:[ \t]*)(?!(?:null|true|false)\b)([A-Za-z_]\w*)([ \t]*,?[ \t]*)$""".r

  def guillemetsAuxValeursNues(json: String): String =
    ValeurNue.replaceAllIn(json, m => java.util.regex.Matcher.quoteReplacement(s"""${m.group(1)}"${m.group(2)}"${m.group(3)}"""))
}

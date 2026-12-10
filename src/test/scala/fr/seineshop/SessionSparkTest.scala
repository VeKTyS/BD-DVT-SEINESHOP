package fr.seineshop

import org.apache.spark.sql.SparkSession
import org.scalatest.{BeforeAndAfterAll, Suite}

import java.nio.charset.StandardCharsets.UTF_8
import java.nio.file.{Files, Path}

/** Session Spark locale partagée par une suite de tests, et petits utilitaires de fichiers. */
trait SessionSparkTest extends BeforeAndAfterAll { self: Suite =>

  lazy val spark: SparkSession =
    SparkSession.builder()
      .master("local[1]")
      .appName(getClass.getSimpleName)
      .config("spark.ui.enabled", "false")
      .config("spark.sql.shuffle.partitions", "1")
      .config("spark.sql.session.timeZone", "UTC")
      .getOrCreate()

  override def afterAll(): Unit = {
    spark.stop()
    super.afterAll()
  }

  /** Crée un dossier temporaire vide. */
  def dossierTemp(): Path = Files.createTempDirectory("seineshop-test")

  /** Écrit un fichier texte (UTF-8) et renvoie son chemin. */
  def ecrire(dossier: Path, nom: String, contenu: String): Path = {
    val fichier = dossier.resolve(nom)
    Files.createDirectories(fichier.getParent)
    Files.write(fichier, contenu.getBytes(UTF_8))
  }
}

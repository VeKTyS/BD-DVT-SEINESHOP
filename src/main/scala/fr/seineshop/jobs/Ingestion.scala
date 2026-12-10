package fr.seineshop.jobs

import fr.seineshop.common.{Config, Spark}
import fr.seineshop.ingestion.Lecteurs
import org.apache.spark.sql.{DataFrame, SparkSession}

/**
 * Étape 1 : lit les 5 sources avec leur schéma et les recopie en Parquet,
 * sans rien corriger. Les étapes suivantes partent de ces copies : on ne
 * relit les 4 185 CSV qu'une fois.
 *
 * Relançable sans risque : chaque sortie est écrasée (mode overwrite).
 */
object Ingestion {

  def sources(spark: SparkSession, data: String): Seq[(String, () => DataFrame)] = Seq(
    "ventes_magasins" -> (() => Lecteurs.ventes(spark, s"$data/ventes_magasins").toDF()),
    "commandes_web"   -> (() => Lecteurs.commandes(spark, s"$data/commandes_web").toDF()),
    "catalogue"       -> (() => Lecteurs.catalogue(spark, s"$data/catalogue_produits.csv").toDF()),
    "clients_crm"     -> (() => Lecteurs.clients(spark, s"$data/clients_crm.csv").toDF()),
    "magasins"        -> (() => Lecteurs.magasins(spark, s"$data/magasins.json").toDF())
  )

  def main(args: Array[String]): Unit = {
    val spark = Spark.session("seineshop-ingestion")

    sources(spark, Config.dataDir).foreach { case (nom, lire) =>
      val debut = System.nanoTime()
      val sortie = s"${Config.rawDir}/$nom"

      val df = lire()
      println(s"\n[ingestion] $nom : schéma")
      df.printSchema()
      df.write.mode("overwrite").parquet(sortie)

      // On compte sur le Parquet écrit, pas sur la source : c'est ce qui a vraiment été sauvé.
      val lignes = spark.read.parquet(sortie).count()
      val secondes = (System.nanoTime() - debut) / 1e9
      println(f"[ingestion] $nom%-16s $lignes%9d lignes -> $sortie ($secondes%.1f s)")
    }

    spark.stop()
  }
}
